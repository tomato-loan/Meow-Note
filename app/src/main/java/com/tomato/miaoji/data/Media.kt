package com.tomato.miaoji.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Media(private val ctx: Context) {
    val dir: File = File(ctx.filesDir, "img").apply { mkdirs() }

    // 图片文件有新到的（同步下载完成等）时加一，列表里还没取到图的卡片据此重试
    val arrivals = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun arrived() {
        arrivals.value++
    }
    private val cache =
        object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
            override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
        }

    fun file(name: String) = File(dir, name)

    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) { importSync(uri) }

    // 在已处于 IO 线程的批量导入中直接调用
    fun importSync(uri: Uri): String {
        val bmp = decode(uri, 2048) ?: throw IllegalStateException("无法读取图片")
        val name = newId() + ".jpg"
        FileOutputStream(file(name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 86, it) }
        return name
    }

    // Android 9 起用 ImageDecoder（支持 HEIF 与旋转信息），更早的系统回退到 BitmapFactory
    private fun decode(uri: Uri, max: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            return runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) {
                    d,
                    info,
                    _ ->
                    val side = maxOf(info.size.width, info.size.height)
                    if (side > max)
                        d.setTargetSampleSize(Integer.highestOneBit(side / max).coerceAtLeast(1))
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
                .getOrNull() ?: legacyDecode(uri, max)
        }
        return legacyDecode(uri, max)
    }

    private fun legacyDecode(uri: Uri, max: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts =
            BitmapFactory.Options().apply {
                inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, max)
            }
        val bmp =
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null
        val rotation = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }
            .getOrDefault(0)
        if (rotation == 0) return bmp
        return Bitmap.createBitmap(
            bmp,
            0,
            0,
            bmp.width,
            bmp.height,
            Matrix().apply { postRotate(rotation.toFloat()) },
            true,
        )
    }

    // 背景图：按长边等比缩放到 max，再逐级降低质量直到不超过 limit 字节
    suspend fun importScaled(uri: Uri, target: File, max: Int = 1600, limit: Int = 450_000) =
        withContext(Dispatchers.IO) {
            val raw = decode(uri, max) ?: throw IllegalStateException("无法读取图片")
            val side = maxOf(raw.width, raw.height)
            val bmp =
                if (side > max)
                    Bitmap.createScaledBitmap(
                        raw,
                        raw.width * max / side,
                        raw.height * max / side,
                        true,
                    )
                else raw
            var q = 88
            var bytes: ByteArray
            do {
                bytes =
                    java.io
                        .ByteArrayOutputStream()
                        .also { bmp.compress(Bitmap.CompressFormat.JPEG, q, it) }
                        .toByteArray()
                q -= 8
            } while (bytes.size > limit && q >= 48)
            target.parentFile?.mkdirs()
            val tmp = File(target.path + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
            evict(target.name)
            target
        }

    // 笔记背景：导入到图片目录，参与同步与备份
    suspend fun importBackground(uri: Uri): String =
        withContext(Dispatchers.IO) {
            val name = newId() + ".jpg"
            importScaled(uri, file(name), 1440, 380_000)
            name
        }

    suspend fun save(bmp: Bitmap, ext: String): String =
        withContext(Dispatchers.IO) {
            val name = newId() + "." + ext
            FileOutputStream(file(name)).use {
                if (ext == "png") bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                else bmp.compress(Bitmap.CompressFormat.JPEG, 86, it)
            }
            name
        }

    suspend fun load(name: String, maxSide: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            val key = "$name@$maxSide"
            cache.get(key)?.let {
                return@withContext it
            }
            val f = file(name)
            if (!f.exists()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            val opts =
                BitmapFactory.Options().apply {
                    inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, maxSide)
                }
            BitmapFactory.decodeFile(f.path, opts)?.also { cache.put(key, it) }
        }

    fun evict(name: String) =
        cache.snapshot().keys.filter { it.startsWith("$name@") }.forEach { cache.remove(it) }

    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0

    fun clean(used: Set<String>) {
        dir.listFiles()?.forEach {
            if (it.name !in used && System.currentTimeMillis() - it.lastModified() > 86_400_000)
                it.delete()
        }
    }

    private fun sampleFor(w: Int, h: Int, max: Int): Int {
        var s = 1
        while (w / (s * 2) >= max || h / (s * 2) >= max) s *= 2
        return s
    }
}
