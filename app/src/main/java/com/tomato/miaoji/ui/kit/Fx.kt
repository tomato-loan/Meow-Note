package com.tomato.miaoji.ui.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion

// 图标换形：两个状态之间的图标（显示/隐藏密码、宫格/列表、置顶/取消、复制/已复制）不再硬切，
// 旧图标边转边缩走、新图标从反方向转着弹进来；减少动态时直接换。
@Composable
fun MorphIcon(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = Dim.icon,
) {
    if (LocalReduceMotion.current) {
        Icon(icon, contentDescription, modifier.size(size), tint = tint)
        return
    }
    AnimatedContent(
        targetState = icon,
        modifier = modifier,
        transitionSpec = {
            (scaleIn(Motion.fastSpatial(), initialScale = MorphFrom) + fadeIn(Motion.fastEffects()))
                .togetherWith(
                    scaleOut(Motion.fastEffects(), targetScale = MorphFrom) +
                        fadeOut(Motion.fastEffects())
                )
                .using(SizeTransform(clip = false))
        },
        label = "morphIcon",
    ) { target ->
        val turn by
            transition.animateFloat(
                transitionSpec = { Motion.fastSpatial() },
                label = "morphTurn",
            ) { state ->
                when (state) {
                    EnterExitState.PreEnter -> -MorphTurn
                    EnterExitState.Visible -> 0f
                    EnterExitState.PostExit -> MorphTurn
                }
            }
        Icon(
            target,
            contentDescription,
            Modifier.size(size).graphicsLayer { rotationZ = turn },
            tint = tint,
        )
    }
}

private const val MorphFrom = 0.4f

/** 数字与汉字并排时的光学下移量（字号的比例）：数字中线约比汉字字面中线高 0.12em */
private const val NumberDrop = 0.12f
private const val MorphTurn = 90f

// 数字滚动：每一位独立滚动，只有变了的那位动；变大从下往上翻、变小从上往下翻，位数增减时新位从侧面长出来。
// 读屏只读完整文字，不逐位播报。非数字字符（单位、小数点）跟着位置一起滚，所以“1.2k”这类简写也能用。
@Composable
fun RollingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    // 数字单独出现（如计数胶囊里）时没有汉字可对齐，不做光学下移，否则会偏下
    optical: Boolean = true,
) {
    val tabular = remember(style) { style.copy(fontFeatureSettings = "tnum") }
    // 数字落在西文基线上，字面比同一行的汉字（居中于整个字身）高出一截，并排时看着“飘”。
    // 只把数字和小数点往下挪一点，汉字单位（万、天）原地不动，两者的视觉中线才能对齐；只移绘制层，不改占位和基线
    val drop = remember(style.fontSize, optical) { if (!optical) 0f else style.fontSize.takeIf { it.isSp }?.value?.times(NumberDrop) ?: 0f }
    val glyph: @Composable (Char) -> Unit = { c ->
        val m =
            if (drop != 0f && (c.isDigit() || c == '.' || c == ','))
                Modifier.graphicsLayer { translationY = drop * density * fontScale }
            else Modifier
        Text(c.toString(), m, style = tabular, color = color, fontWeight = fontWeight, maxLines = 1)
    }
    if (LocalReduceMotion.current) {
        Row(modifier.clearAndSetSemantics { contentDescription = text }) { text.forEach { glyph(it) } }
        return
    }
    val previous = remember { mutableStateOf(text) }
    // 方向在值变化的那一帧定下来，动画途中重组不会反向
    val up = remember(text) { rollUp(previous.value, text) }
    SideEffect { previous.value = text }
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        val chars = text.toList()
        chars.forEachIndexed { i, ch ->
            // 从右往左编号：个位永远是同一个槽位，位数增减不会让所有位一起乱滚
            key(chars.size - i) {
                AnimatedContent(
                    targetState = ch,
                    modifier = Modifier.clipToBounds(),
                    transitionSpec = {
                        (slideInVertically(Motion.fastSpatial()) { if (up) it else -it } +
                                fadeIn(Motion.fastEffects()))
                            .togetherWith(
                                slideOutVertically(Motion.fastSpatial()) { if (up) -it else it } +
                                    fadeOut(Motion.fastEffects())
                            )
                            .using(SizeTransform(clip = false))
                    },
                    label = "roll",
                ) { c -> glyph(c) }
            }
        }
    }
}

/** 单独放在徽标、计数胶囊里的数字：去掉行高上下的留白并居中，且不做光学下移，数字才落在容器正中 */
fun TextStyle.centeredDigits(): TextStyle =
    copy(
        lineHeightStyle =
            androidx.compose.ui.text.style.LineHeightStyle(
                androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
            )
    )

@Composable
fun RollingNumber(
    value: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    optical: Boolean = true,
) = RollingText(value.toString(), modifier, style, color, fontWeight, optical)

// 两个文本代表的数值比较；解析不出数字（如“—”）时按增加处理
internal fun rollUp(old: String, new: String): Boolean {
    val a = old.filter { it.isDigit() || it == '.' || it == '-' }.toDoubleOrNull()
    val b = new.filter { it.isDigit() || it == '.' || it == '-' }.toDoubleOrNull()
    if (a == null || b == null) return true
    return b >= a
}

// 数值变化时轻轻一跳（不改布局，只放缩绘制层），用于计数徽标等不适合滚动的地方
@Composable
fun Modifier.bumpOn(key: Any?, peak: Float = BumpPeak): Modifier {
    if (LocalReduceMotion.current) return this
    val s = remember { Animatable(1f) }
    val first = remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first.value) {
            first.value = false
            return@LaunchedEffect
        }
        s.snapTo(peak)
        s.animateTo(1f, Motion.bouncy())
    }
    return graphicsLayer {
        scaleX = s.value
        scaleY = s.value
    }
}

private const val BumpPeak = 1.12f
