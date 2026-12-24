package com.tomato.miaoji.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.theme.Easing
import com.tomato.miaoji.ui.theme.Radius

// 输入框：与后台 Web、分享页的 .field 同一套表达。
// 静止时上角收窄（4dp）、下角圆（像托着文字的底座），聚焦时四角一起长成大圆角（300ms 弹一下）；
// 校验出错的那一刻左右轻摇一次（nudge 360ms），之后保持错误色，不反复晃。
@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = androidx.compose.material3.LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    prefix: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
    @Suppress("UNUSED_PARAMETER") shape: Shape? = null,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val source = interactionSource ?: remember { com.tomato.miaoji.ui.kit.HeldInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val reduce = LocalReduceMotion.current
    val top by
        animateDpAsState(
            if (focused) Radius.l else FieldRestTop,
            if (reduce) snap() else tween(FieldMorphMs, easing = Easing.webSpring),
            label = "fieldTop",
        )
    val dialogShakes = LocalDialogError.current
    val nudge = remember { Animatable(0f) }
    var wasError by remember { mutableStateOf(isError) }
    LaunchedEffect(isError) {
        // 对话框里报错时整张卡片已经摇过一次（MiaoDialog），输入框不再叠一层
        if (isError && !wasError && !reduce && !dialogShakes) {
            nudge.snapTo(0f)
            nudge.animateTo(
                0f,
                keyframes {
                    durationMillis = NudgeMs
                    -NudgePx at NudgeMs / 4 using Easing.standard
                    NudgePx at NudgeMs * 3 / 4 using Easing.standard
                },
            )
        }
        wasError = isError
    }
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.graphicsLayer { translationX = nudge.value * density },
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        interactionSource = source,
        // 上角超过下角的部分不画：弹簧越过终点时也不会比下角更圆
        shape =
            RoundedCornerShape(
                topStart = top.coerceIn(0.dp, Radius.l),
                topEnd = top.coerceIn(0.dp, Radius.l),
                bottomStart = Radius.l,
                bottomEnd = Radius.l,
            ),
        colors = colors,
    )
}

// 对话框正在显示校验错误：里面的输入框跟着标成错误色
val LocalDialogError = androidx.compose.runtime.compositionLocalOf { false }

private val FieldRestTop = 4.dp
private const val FieldMorphMs = 300
private const val NudgeMs = 360
private const val NudgePx = 4f // dp，translationX 时乘 density
