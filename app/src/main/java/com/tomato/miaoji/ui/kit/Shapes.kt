@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.kit

import androidx.compose.material3.toShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// 曲奇形：半径随角度做余弦起伏，depth 为 0 时退化为圆；起伏深度按瓣数封顶，保证谷底圆润不出尖角
data class CookieShape(val lobes: Int = 10, val depth: Float = 0.06f, val turn: Float = 0f) :
    Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = min(cx, cy)
        val d = depth.coerceIn(0f, min(0.2f, SOFTNESS / (lobes * lobes)))
        val steps = 240
        val path = Path()
        for (i in 0..steps) {
            val a = 2 * PI * i / steps
            val rr = r * (1f - d + d * cos(lobes * (a + turn)).toFloat())
            val x = cx + rr * cos(a - PI / 2).toFloat()
            val y = cy + rr * sin(a - PI / 2).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

// 深度乘瓣数平方即谷底曲率，取 1.4 时轮廓全程平滑
private const val SOFTNESS = 1.4f

// 空状态与强调图形：M3 Expressive 的四角曲奇（4-sided cookie），全 App 只用在空状态和悬浮快记的悬浮球两处
val BlobShape: Shape
    @androidx.compose.runtime.Composable
    get() = androidx.compose.material3.MaterialShapes.Cookie4Sided.toShape()
val BadgeShape = CookieShape(lobes = 6, depth = 0.05f)
