package com.tomato.miaoji.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 渲染结果：已按屏幕比例裁好的图，以及每条横带最暗与最亮一成像素的亮度（sRGB 伽马域，0..1）
class WallArt(val bitmap: Bitmap, val dark: FloatArray, val bright: FloatArray)

// 全局背景图：单文件存放在私有目录，不进入附件管理；裁切、模糊和亮度分析都在后台线程完成
class Wallpaper(ctx: Context, private val media: Media) {
    val file = File(ctx.filesDir, "wallpaper/wall.jpg")

    suspend fun set(uri: Uri): Pair<Float, Float>? {
        media.importScaled(uri, file, 1600, 520_000)
        return accent()
    }

    fun clear() {
        file.delete()
    }

    suspend fun render(width: Int, height: Int, blur: Int, focus: Int): WallArt? =
        withContext(Dispatchers.IO) {
            if (!file.exists() || width <= 0 || height <= 0) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0) return@withContext null
            val longest = maxOf(width, height)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longest) sample *= 2
            val src =
                BitmapFactory.decodeFile(
                    file.path,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: return@withContext null
            // 先缩小再模糊：模糊越强，用的像素越少，显示时由 GPU 放大
            val down = if (blur <= 0) 1 else (4 + blur / 12).coerceAtMost(12)
            val cap = minOf(1f, maxOf(src.width, src.height).toFloat() / longest) / down
            val outW = (width * cap).roundToInt().coerceAtLeast(8)
            val outH = (height * cap).roundToInt().coerceAtLeast(8)
            val cropped = crop(src, outW, outH, focus)
            if (cropped !== src) src.recycle()
            val art =
                if (blur > 0)
                    boxBlur(cropped, (blur / down / 2 + 1).coerceIn(1, 12)).also {
                        cropped.recycle()
                    }
                else cropped
            val (dark, bright) = profile(art)
            WallArt(art, dark, bright)
        }

    // 按目标比例裁切，focus：0 靠上、1 居中、2 靠下
    private fun crop(src: Bitmap, w: Int, h: Int, focus: Int): Bitmap {
        val target = w.toFloat() / h
        val ratio = src.width.toFloat() / src.height
        val r =
            if (ratio > target) {
                val cw = (src.height * target).roundToInt()
                val x = (src.width - cw) / 2
                Rect(x, 0, x + cw, src.height)
            } else {
                val ch = (src.width / target).roundToInt()
                val y =
                    when (focus) {
                        0 -> 0
                        2 -> src.height - ch
                        else -> (src.height - ch) / 2
                    }
                Rect(0, y, src.width, y + ch)
            }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, r, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    // 横向分带统计亮度：文字对比度取决于最不利的那部分像素
    private fun profile(bmp: Bitmap, bands: Int = BANDS): Pair<FloatArray, FloatArray> {
        val sw = 32
        val sh = bands * 4
        val small = Bitmap.createScaledBitmap(bmp, sw, sh, true)
        val px = IntArray(sw * sh).also { small.getPixels(it, 0, sw, 0, 0, sw, sh) }
        if (small !== bmp) small.recycle()
        val dark = FloatArray(bands)
        val bright = FloatArray(bands)
        val buf = FloatArray(sw * 4)
        for (b in 0 until bands) {
            for (i in buf.indices) buf[i] = luma(px[b * sw * 4 + i])
            buf.sort()
            dark[b] = buf[buf.size / 10]
            bright[b] = buf[buf.size - 1 - buf.size / 10]
        }
        return dark to bright
    }

    // 主色：按色相分桶，以饱和度和明度加权，取最集中的一桶
    private suspend fun accent(): Pair<Float, Float>? =
        withContext(Dispatchers.IO) {
            val bmp =
                BitmapFactory.decodeFile(
                    file.path,
                    BitmapFactory.Options().apply { inSampleSize = 8 },
                ) ?: return@withContext null
            val small = Bitmap.createScaledBitmap(bmp, 48, 48, true)
            val px = IntArray(48 * 48).also { small.getPixels(it, 0, 48, 0, 0, 48, 48) }
            val weight = FloatArray(36)
            val satSum = FloatArray(36)
            val hsv = FloatArray(3)
            for (c in px) {
                android.graphics.Color.colorToHSV(c, hsv)
                val w = hsv[1] * hsv[1] * hsv[2]
                if (hsv[1] < 0.12f || hsv[2] < 0.15f) continue
                val k = (hsv[0] / 10f).toInt().coerceIn(0, 35)
                weight[k] += w
                satSum[k] += hsv[1] * w
            }
            val best =
                weight.indices.maxByOrNull {
                    weight[it] + 0.5f * (weight[(it + 35) % 36] + weight[(it + 1) % 36])
                } ?: return@withContext null
            if (weight[best] <= 0f) return@withContext null
            (best * 10f + 5f) to (satSum[best] / weight[best]).coerceIn(0.32f, 0.66f)
        }

    private fun boxBlur(bmp: Bitmap, r: Int): Bitmap {
        val w = bmp.width
        val h = bmp.height
        val a = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        val b = IntArray(w * h)
        repeat(3) {
            pass(a, b, w, h, r, true)
            pass(b, a, w, h, r, false)
        }
        return Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val lines = if (horizontal) h else w
        val div = 2 * r + 1
        for (line in 0 until lines) {
            var sr = 0
            var sg = 0
            var sb = 0
            fun at(i: Int): Int {
                val k = i.coerceIn(0, len - 1)
                return if (horizontal) src[line * w + k] else src[k * w + line]
            }
            for (i in -r..r) {
                val c = at(i)
                sr += c shr 16 and 0xff
                sg += c shr 8 and 0xff
                sb += c and 0xff
            }
            for (i in 0 until len) {
                val out = if (horizontal) line * w + i else i * w + line
                dst[out] = (0xff shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val add = at(i + r + 1)
                val sub = at(i - r)
                sr += (add shr 16 and 0xff) - (sub shr 16 and 0xff)
                sg += (add shr 8 and 0xff) - (sub shr 8 and 0xff)
                sb += (add and 0xff) - (sub and 0xff)
            }
        }
    }

    companion object {
        const val BANDS = 24

        fun luma(c: Int): Float =
            (0.2126f * (c shr 16 and 0xff) +
                0.7152f * (c shr 8 and 0xff) +
                0.0722f * (c and 0xff)) / 255f
    }
}
