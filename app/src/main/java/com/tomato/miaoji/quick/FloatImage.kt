package com.tomato.miaoji.quick

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 自定义悬浮球图片：缩到长边 FLOAT_IMAGE_SIDE 存成 PNG（保留透明背景），放在单独目录里，不参与笔记附件的清理与同步
object FloatImage {
    private fun dir(ctx: Context) = File(ctx.filesDir, "float").apply { mkdirs() }

    fun file(ctx: Context, name: String) = File(dir(ctx), name)

    @Volatile private var cached: Pair<String, Bitmap>? = null

    suspend fun save(ctx: Context, uri: Uri): String =
        withContext(Dispatchers.IO) {
            val bmp = decode(ctx, uri) ?: error("无法读取图片")
            val name = "ball-${System.currentTimeMillis()}.png"
            FileOutputStream(file(ctx, name)).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            dir(ctx).listFiles()?.filter { it.name != name }?.forEach { it.delete() }
            cached = name to bmp
            name
        }

    fun clear(ctx: Context) {
        dir(ctx).listFiles()?.forEach { it.delete() }
        cached = null
    }

    suspend fun load(ctx: Context, name: String): Bitmap? =
        withContext(Dispatchers.IO) {
            if (name.isEmpty()) return@withContext null
            cached
                ?.takeIf { it.first == name }
                ?.let {
                    return@withContext it.second
                }
            val f = file(ctx, name)
            if (!f.exists()) return@withContext null
            BitmapFactory.decodeFile(f.path)?.also { cached = name to it }
        }

    private fun decode(ctx: Context, uri: Uri): Bitmap? {
        val side = FLOAT_IMAGE_SIDE
        if (Build.VERSION.SDK_INT >= 28)
            return runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) {
                    d,
                    info,
                    _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val s = side.toFloat() / maxOf(w, h)
                    if (s < 1f)
                        d.setTargetSize(
                            (w * s).toInt().coerceAtLeast(1),
                            (h * s).toInt().coerceAtLeast(1),
                        )
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
                .getOrNull()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (
            bounds.outWidth / (sample * 2) >= side || bounds.outHeight / (sample * 2) >= side
        ) sample *= 2
        val raw =
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(
                    it,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                )
            } ?: return null
        val m = maxOf(raw.width, raw.height)
        return if (m > side)
            Bitmap.createScaledBitmap(raw, raw.width * side / m, raw.height * side / m, true)
        else raw
    }

    // 悬浮球最大 60dp，按 4 倍密度留够清晰度
    private const val FLOAT_IMAGE_SIDE = 320
}
