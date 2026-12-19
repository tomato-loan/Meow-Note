package com.tomato.miaoji.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// 背景图上的文字可读性：按 WCAG 对比度公式，为每条横带求出让文字达标所需的最小遮罩浓度
object Legibility {
    // 可读性档位对应的对比度目标：正文、次要文字、强调色
    val targets =
        listOf(
            floatArrayOf(0f, 0f, 0f),
            floatArrayOf(4.5f, 3f, 3f),
            floatArrayOf(7f, 4.5f, 4.5f),
        )

    fun linear(c: Float): Float =
        if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

    fun contrast(a: Float, b: Float): Float = (max(a, b) + 0.05f) / (min(a, b) + 0.05f)

    // 所有亮度均为 sRGB 伽马域 0..1；返回遮罩不透明度 0..1
    fun required(bg: Float, surface: Float, text: Float, target: Float): Float {
        if (target <= 1f) return 0f
        val ty = linear(text)
        fun ok(a: Float) = contrast(ty, linear(surface * a + bg * (1f - a))) >= target
        if (ok(0f)) return 0f
        if (!ok(1f)) return 1f
        var lo = 0f
        var hi = 1f
        repeat(14) {
            val m = (lo + hi) / 2f
            if (ok(m)) hi = m else lo = m
        }
        return hi
    }

    // texts：每项为 文字亮度 与 目标对比度；floor 为用户设定的最低遮罩
    fun scrim(
        dark: FloatArray,
        bright: FloatArray,
        surface: Float,
        texts: List<Pair<Float, Float>>,
        floor: Float,
    ): FloatArray {
        val n = dark.size
        val raw =
            FloatArray(n) { i ->
                var a = floor
                for ((t, target) in texts) {
                    val bg = if (t < surface) dark[i] else bright[i]
                    a = max(a, required(bg, surface, t, target))
                }
                a
            }
        // 先向相邻横带扩张再平滑，渐变不出现断层，且任何位置都不低于所需浓度
        val d = FloatArray(n) { i -> max(raw[max(i - 1, 0)], max(raw[i], raw[min(i + 1, n - 1)])) }
        return FloatArray(n) { i -> (d[max(i - 1, 0)] + 2f * d[i] + d[min(i + 1, n - 1)]) / 4f }
    }
}
