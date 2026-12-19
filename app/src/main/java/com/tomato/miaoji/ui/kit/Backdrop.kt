package com.tomato.miaoji.ui.kit

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.data.Legibility
import com.tomato.miaoji.data.Settings
import com.tomato.miaoji.data.WallArt
import com.tomato.miaoji.data.Wallpaper
import com.tomato.miaoji.ui.theme.LocalDark
import com.tomato.miaoji.ui.theme.Motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 当前页面是否铺着背景图；为真时页面底色透明，让背景透出
val LocalBackdrop = compositionLocalOf { false }

// 页面底色：有背景图时透明，否则为 surface
@Composable
fun pageColor(): Color =
    if (LocalBackdrop.current) Color.Transparent else MaterialTheme.colorScheme.surface

// 背景图色调选项
val WallTones = listOf("原色", "柔和", "黑白", "染色")
val WallFocus = listOf("靠上", "居中", "靠下")
val WallGuards = listOf("关闭", "标准", "增强")

// 全局背景层：图片按屏幕比例裁切，再叠一层按亮度逐段计算的渐变遮罩，保证文字对比度
@Composable
fun WallpaperLayer(s: Settings) {
    val surface = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxSize().background(surface)) {
        if (s.wallpaper != 0L) WallView(s, Modifier.fillMaxSize())
    }
}

// 背景图本体：设置页的预览与全局背景共用，所见即所得
@Composable
fun WallView(s: Settings, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.coerceIn(1, 4096)
        val h = constraints.maxHeight.coerceIn(1, 4096)
        val art by
            produceState<WallArt?>(null, s.wallpaper, s.wallBlur, s.wallFocus, w, h) {
                value =
                    runCatching {
                            MiaojiApp.instance.wallpaper.render(w, h, s.wallBlur, s.wallFocus)
                        }
                        .getOrNull()
            }
        Crossfade(art, animationSpec = Motion.standard(), label = "wall") { a ->
            if (a != null) WallImage(a, s, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun WallImage(art: WallArt, s: Settings, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalDark.current
    val tone =
        remember(s.wallTone, scheme.primary, dark) { Tone.of(s.wallTone, scheme.primary, dark) }
    val alphas =
        remember(
            art,
            tone,
            s.wallGuard,
            s.wallDim,
            scheme.surface,
            scheme.onSurface,
            scheme.onSurfaceVariant,
            scheme.primary,
        ) {
            val t = Legibility.targets[s.wallGuard.coerceIn(0, 2)]
            val texts =
                listOf(
                    luma(scheme.onSurface) to t[0],
                    luma(scheme.onSurfaceVariant) to t[1],
                    luma(scheme.primary) to t[2],
                )
            Legibility.scrim(
                tone.map(art.dark),
                tone.map(art.bright),
                luma(scheme.surface),
                texts,
                s.wallDim / 100f,
            )
        }
    val surface = scheme.surface.toArgb()
    // 色调与遮罩预先合成进一张位图，每帧只画一张图，滚动时不再逐像素计算渐变与滤镜
    val baked by
        produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, art, tone, alphas, surface) {
            value =
                withContext(Dispatchers.Default) {
                    bake(art.bitmap, tone.matrix, alphas, surface).asImageBitmap()
                }
        }
    val align =
        when (s.wallFocus) {
            0 -> Alignment.TopCenter
            2 -> Alignment.BottomCenter
            else -> Alignment.Center
        }
    baked?.let {
        Image(
            it,
            null,
            contentScale = ContentScale.Crop,
            alignment = align,
            filterQuality = FilterQuality.Low,
            modifier = modifier.graphicsLayer(),
        )
    }
}

private fun bake(
    src: android.graphics.Bitmap,
    matrix: FloatArray?,
    alphas: FloatArray,
    surface: Int,
): android.graphics.Bitmap {
    val out =
        android.graphics.Bitmap.createBitmap(
            src.width,
            src.height,
            android.graphics.Bitmap.Config.ARGB_8888,
        )
    val canvas = android.graphics.Canvas(out)
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    if (matrix != null) paint.colorFilter = android.graphics.ColorMatrixColorFilter(matrix)
    canvas.drawBitmap(src, 0f, 0f, paint)
    val last = (alphas.size - 1).coerceAtLeast(1)
    val colors =
        IntArray(alphas.size) { i ->
            (surface and 0xFFFFFF) or ((alphas[i].coerceIn(0f, 1f) * 255).toInt() shl 24)
        }
    val stops = FloatArray(alphas.size) { it.toFloat() / last }
    paint.colorFilter = null
    paint.shader =
        android.graphics.LinearGradient(
            0f,
            0f,
            0f,
            src.height.toFloat(),
            colors,
            stops,
            android.graphics.Shader.TileMode.CLAMP,
        )
    canvas.drawRect(0f, 0f, src.width.toFloat(), src.height.toFloat(), paint)
    return out
}

private fun luma(c: Color) = Wallpaper.luma(c.toArgb())

// 色调：颜色矩阵在合成背景时生效，同时给出亮度映射供遮罩计算
private class Tone(val matrix: FloatArray?, private val shadow: Float, private val light: Float) {
    fun map(v: FloatArray) =
        if (matrix == null || shadow < 0f) v
        else FloatArray(v.size) { shadow + v[it] * (light - shadow) }

    override fun equals(other: Any?) =
        other is Tone && other.matrix.contentEquals(matrix) && other.shadow == shadow

    override fun hashCode() = matrix.contentHashCode()

    companion object {
        fun of(kind: Int, primary: Color, dark: Boolean): Tone =
            when (kind) {
                1 -> Tone(saturation(0.4f), -1f, -1f)
                2 -> Tone(saturation(0f), -1f, -1f)
                3 -> {
                    val lo = lerp(primary, Color.Black, if (dark) 0.72f else 0.5f)
                    val hi = lerp(primary, Color.White, if (dark) 0.3f else 0.82f)
                    Tone(duotone(lo, hi), luma(lo), luma(hi))
                }
                else -> Tone(null, -1f, -1f)
            }

        private fun saturation(v: Float) =
            android.graphics.ColorMatrix().apply { setSaturation(v) }.array

        // 双色调：按像素亮度在暗色与亮色之间插值
        private fun duotone(lo: Color, hi: Color): FloatArray {
            fun row(l: Float, h: Float) =
                floatArrayOf((h - l) * 0.2126f, (h - l) * 0.7152f, (h - l) * 0.0722f, 0f, l * 255f)
            return row(lo.red, hi.red) +
                row(lo.green, hi.green) +
                row(lo.blue, hi.blue) +
                floatArrayOf(0f, 0f, 0f, 1f, 0f)
        }
    }
}
