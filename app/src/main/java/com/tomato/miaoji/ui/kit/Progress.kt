@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion

// 透明度令牌：进度环轨道在彩色容器上的强度
private const val TrackAlpha = 0.16f

// 定量波浪进度环：数值变化时用 slowSpatial 过渡，中间可放图标或百分比
@Composable
fun ProgressRing(
    progress: Float,
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val value = remember { Animatable(0f) }
    LaunchedEffect(progress) { value.animateTo(progress.coerceIn(0f, 1f), Motion.slowSpatial()) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        CircularWavyProgressIndicator(
            progress = { value.value.coerceIn(0f, 1f) },
            modifier = Modifier.size(size),
            color = color,
            trackColor = color.copy(alpha = TrackAlpha),
        )
        content()
    }
}

// 定量波浪进度条：上传、下载、导出等有真实进度的流程
@Composable
fun ProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    LinearWavyProgressIndicator(
        progress = progress,
        modifier = modifier,
        color = color,
        trackColor = color.copy(alpha = TrackAlpha),
    )
}

// 5 秒内的短等待：按钮内、图标位的小号加载形状
@Composable
fun Busy(
    modifier: Modifier = Modifier,
    size: Dp = Dim.icon,
    color: Color = LoadingIndicatorDefaults.indicatorColor,
) {
    LoadingIndicator(modifier.size(size), color = color)
}

// 整块区域等待：不带底座的 Standalone 加载形状，标准 48dp
@Composable
fun BusyBlock(modifier: Modifier = Modifier) {
    LoadingIndicator(modifier.size(Dim.touch))
}
