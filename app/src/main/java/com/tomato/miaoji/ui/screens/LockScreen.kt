package com.tomato.miaoji.ui.screens

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.ui.PinMode
import com.tomato.miaoji.ui.Session
import com.tomato.miaoji.ui.kit.IconButton
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.launch

@Composable
fun PinPad(
    title: String,
    mode: PinMode,
    onCancel: (() -> Unit)?,
    showBiometric: Boolean,
    onBiometric: () -> Unit,
    onSuccess: () -> Unit,
) {
    val prefs = MiaojiApp.instance.prefs
    val haptic = LocalHapticFeedback.current
    var input by remember { mutableStateOf("") }
    var first by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf("") }
    var errors by remember { mutableIntStateOf(0) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val heading =
        when {
            mode == PinMode.Create && first != null -> "再次输入密码"
            else -> title
        }

    fun fail(msg: String) {
        hint = msg
        haptic.performHapticFeedback(HapticFeedbackType.Reject)
        scope.launch {
            for (x in listOf(18f, -14f, 10f, -6f, 0f)) shake.animateTo(x, Motion.fastSpatial())
        }
        input = ""
    }

    fun submit(p: String) {
        when (mode) {
            PinMode.Verify ->
                if (prefs.checkPin(p)) onSuccess()
                else {
                    errors++
                    fail("密码不正确，已错误 $errors 次")
                }
            PinMode.Create -> {
                val f = first
                if (f == null) {
                    first = p
                    input = ""
                    hint = ""
                } else if (f == p) {
                    prefs.setPin(p)
                    onSuccess()
                } else {
                    first = null
                    fail("两次输入不一致，请重新设置")
                }
            }
        }
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            if (onCancel != null) {
                IconButton(
                    onClick = tapped(action = onCancel),
                    modifier = Modifier.align(Alignment.TopStart).padding(Space.xs),
                ) {
                    Icon(Icons.Rounded.Close, "关闭")
                }
            }
            Column(
                Modifier.widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.x4, vertical = Space.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    heading,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Space.xxl))
                Row(
                    Modifier.graphicsLayer { translationX = shake.value * density },
                    horizontalArrangement = Arrangement.spacedBy(Space.l),
                ) {
                    repeat(4) { i -> PinDot(filled = i < input.length) }
                }
                Spacer(Modifier.height(Space.l))
                Text(
                    hint.ifEmpty { " " },
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (hint.startsWith("密码不正确") || hint.startsWith("两次"))
                            MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.x3))
                val keys =
                    listOf(
                        "1",
                        "2",
                        "3",
                        "4",
                        "5",
                        "6",
                        "7",
                        "8",
                        "9",
                        if (showBiometric) "bio" else "",
                        "0",
                        "del",
                    )
                keys.chunked(3).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.l),
                    ) {
                        row.forEach { k ->
                            Box(
                                Modifier.weight(1f).aspectRatio(1.25f),
                                contentAlignment = Alignment.Center,
                            ) {
                                when (k) {
                                    "" -> Unit
                                    "bio" ->
                                        KeyButton(onClick = onBiometric) {
                                            Icon(
                                                Icons.Rounded.Fingerprint,
                                                "使用生物识别",
                                                modifier = Modifier.size(28.dp),
                                            )
                                        }
                                    "del" ->
                                        KeyButton(
                                            onClick = {
                                                if (input.isNotEmpty())
                                                    haptic.performHapticFeedback(
                                                        HapticFeedbackType.KeyboardTap
                                                    )
                                                input = input.dropLast(1)
                                            }
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Backspace,
                                                "删除",
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }
                                    else ->
                                        KeyButton(
                                            onClick =
                                                tapped {
                                                    if (input.length < 4) {
                                                        input += k
                                                        haptic.performHapticFeedback(
                                                            HapticFeedbackType.KeyboardTap
                                                        )
                                                        if (input.length == 4) submit(input)
                                                    }
                                                }
                                        ) {
                                            Text(k, style = MaterialTheme.typography.headlineMedium)
                                        }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(Space.s))
                }
            }
        }
    }
}

@Composable
private fun PinDot(filled: Boolean) {
    val size by animateDpAsState(if (filled) 16.dp else 12.dp, Motion.bouncy(), label = "dot")
    val color by
        animateColorAsState(
            if (filled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
            Motion.fastEffects(),
            label = "dotc",
        )
    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).clip(CircleShape).background(color))
    }
}

@Composable
private fun KeyButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    Box(
        Modifier.size(72.dp)
            .pressScale(source, 0.9f)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = tapped(action = onClick),
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
fun AppLockScreen() {
    val activity = LocalContext.current as? Activity
    val bio =
        activity != null &&
            MiaojiApp.instance.prefs.settings.value.biometric &&
            Session.biometricAvailable(activity)
    val unlock = { Session.appLocked.value = false }
    LaunchedEffect(Unit) {
        if (bio && activity != null) Session.biometric(activity, "解锁喵记", unlock) {}
    }
    PinPad(
        "输入密码解锁喵记",
        PinMode.Verify,
        onCancel = null,
        showBiometric = bio,
        onBiometric = { if (activity != null) Session.biometric(activity, "解锁喵记", unlock) {} },
        onSuccess = unlock,
    )
}
